import com.example.smartshopping.DemoAgentOptimizer;
import com.example.smartshopping.DemoScenarioEngine;
import com.example.smartshopping.ProductNameMatcher;
import java.util.*;
public class DemoAgentOptimizerTest{
  static int passed=0;
  static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);passed++;}
  static DemoAgentOptimizer.Item x(String id,int price,int target,double p,int override){return new DemoAgentOptimizer.Item(id,price,target,price+1000,override,p,true);}
  public static void main(String[] args){
    var plan=DemoAgentOptimizer.optimize(Arrays.asList(x("a",8000,8500,.8,0),x("b",9000,9200,.7,0),x("c",20000,22000,.9,0)),17000);
    check(plan.total<=17000,"budget bound");
    check(plan.count==2,"2 candidates selected");
    check(plan.decisions.get(0).selected&&plan.decisions.get(1).selected,"optimizer selects pair");
    plan=DemoAgentOptimizer.optimize(Arrays.asList(x("a",8000,8500,.2,0),x("b",9000,8000,.7,0)),30000);
    check(plan.count==0,"threshold & target filters");
    plan=DemoAgentOptimizer.optimize(Arrays.asList(x("a",8000,8500,.2,1),x("b",9000,10000,.9,-1)),5000);
    check(plan.count==1 && plan.total==8000,"manual pinned allowed exceed with warning");
    check(plan.decisions.get(1).reason.contains("사용자"),"explicit manual exclusion");
    plan=DemoAgentOptimizer.optimize(Arrays.asList(x("a",8000,8500,.8,0)),0);
    check(plan.count==0,"zero budget");
    plan=DemoAgentOptimizer.optimize(Collections.emptyList(),30000);
    check(plan.count==0,"empty list");
    int ref=10000,current=9500,target=9000;
    check(DemoScenarioEngine.price(DemoScenarioEngine.FLASH,ref,current,target,0,new Random(3))<=target,"flash markdown");
    check(DemoScenarioEngine.price(DemoScenarioEngine.BUDGET,ref,current,target,0,new Random(3))==current,"budget scenario unchanged price");
    check(DemoScenarioEngine.price(DemoScenarioEngine.INFLATION,ref,current,target,0,new Random(3))>ref,"inflation rise");
    check(DemoScenarioEngine.price(DemoScenarioEngine.NORMAL,ref,current,target,0,new Random(7))==DemoScenarioEngine.price(DemoScenarioEngine.NORMAL,ref,current,target,0,new Random(7)),"seed reproducible");
    check(ProductNameMatcher.suggest(Arrays.asList("햇반 210g","진라면 순한맛 5입"),"햇반",4).size()==1,"fuzzy prefix");
    check(ProductNameMatcher.suggest(Arrays.asList("햇반 210g","햇반 130g"),"햇반",4).size()==2,"ambiguous match not auto-selected");
    System.out.println("PASS "+passed+" tests");
  }
}
